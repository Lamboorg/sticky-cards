package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.PackInfo

private fun mb(bytes: Long) = if (bytes < 1_000_000) "%.1f MB".format(bytes / 1e6) else "${(bytes + 500_000) / 1_000_000} MB"

@Composable
fun AudioScreen(s: AppState) {
    BackHandler { s.audioScreen = false }
    val v = s.app.voice
    val st = s.settings
    val pal = LocalPal.current
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        loading = true
        failed = false
        try {
            v.refresh()
        } catch (e: Exception) {
            failed = true
        }
        loading = false
    }
    val rev = v.installedRev
    val packs = v.packs
    Column(Modifier.fillMaxSize()) {
        TopBar(left = { BackButton("設定", { s.audioScreen = false }) }, center = { TitleText("音声パック") })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "本物の声を優先します：Kanji alive と WaniKani のネイティブの録音。録音がない言葉と漢字の読みは " +
                    "${v.voiceCredit ?: "VOICEVOX"} の声です。どのファイルも辞書の読みと一致するものだけを使うので、読み間違いはありません。" +
                    "ダウンロードした後はオフラインで使えます。",
                color = pal.text, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().background(pal.row).padding(16.dp),
            )
            if (packs.isEmpty()) {
                Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.width(24.dp).height(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("パックの一覧を読み込み中…", color = pal.sub)
                    } else if (failed) {
                        Text("読み込めませんでした（ネットワーク）", color = pal.sub, modifier = Modifier.weight(1f))
                        BarButton("再試行", { retry++ })
                    }
                }
            } else {
                SectionHeader("パック")
                for (p in packs) PackRow(s, p, rev)
                val missing = packs.filter { !v.isInstalled(it.id) && !s.downloads.containsKey(it.id) }
                if (missing.isNotEmpty()) {
                    NavRow("全部ダウンロード（${mb(missing.sumOf { it.bytes })}）", titleColor = Accent) {
                        missing.forEach { s.downloadPack(it) }
                    }
                }
                val used = remember(rev) { v.installedBytes() }
                Text("使用中: ${mb(used)}", color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
            SectionHeader("設定")
            SwitchRow(
                "関西アクセントの録音も使う", st.kansaiVoice,
                sub = "WaniKaniの女性の声は関西アクセント。オフにすると標準語の録音かVOICEVOXだけ",
            ) { st.kansaiVoice = it }
            SwitchRow(
                "録音がない時は端末の音声合成", st.ttsFallback,
                sub = "かなの読みを渡すので、読み方は間違えません（音声エンジンが必要）",
            ) { st.ttsFallback = it }
            NavRow("テスト：確保（かくほ）") { s.speakWord("確保", "かくほ") }
            NavRow("テスト：確（漢字の読み）") { s.speakCard(s.store.makeKanjiCard("確")) }
            SectionHeader("出典")
            Text(
                "録音: Kanji alive（CC BY 4.0）、WaniKani / Tofugu（CC BY-SA 4.0）\n" +
                    "音声合成: ${v.voiceCredit ?: "VOICEVOX:九州そら"}\n" +
                    "録音は無音のカット・音量の調整・Opusへの変換をしています。",
                color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp),
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun PackRow(s: AppState, p: PackInfo, rev: Int) {
    val pal = LocalPal.current
    val v = s.app.voice
    val installed = remember(rev, p.id) { v.isInstalled(p.id) }
    val progress = s.downloads[p.id]
    RowCell {
        Column(Modifier.weight(1f)) {
            Text(p.name, fontSize = 17.sp, color = pal.text, fontWeight = FontWeight.Medium)
            Text("${p.words}語 ・ ${mb(p.bytes)}", fontSize = 13.sp, color = pal.sub)
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.width(10.dp))
        when {
            progress != null -> Text("${(progress * 100).toInt()}%", color = pal.sub)
            installed -> BarButton("削除", { v.delete(p) }, Color(0xFFE53935))
            else -> BarButton("ダウンロード", { s.downloadPack(p) })
        }
    }
}

@Composable
fun PackPrompt(s: AppState, p: PackInfo) {
    AlertDialog(
        onDismissRequest = { s.packPrompt = null },
        title = { Text("本物の声をダウンロード？") },
        text = {
            Text(
                "この言葉の音声は「${p.name}」のパック（${mb(p.bytes)}）に入っています。ダウンロードすると、" +
                    "ネイティブの録音（なければVOICEVOX）で、オフラインでも聞けます。",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                s.downloadPack(p)
                s.packPrompt = null
            }) { Text("ダウンロード") }
        },
        dismissButton = {
            TextButton(onClick = {
                s.packPrompt = null
                s.audioScreen = true
            }) { Text("全部見る") }
        },
    )
}
