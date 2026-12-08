package com.lamboorg.stickycards.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.BuildConfig
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.StudyMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DeckAccent = Color(0xFF6A49C0)
private val StudyAccent = Color(0xFFAE45C0)
private val OtherAccent = Color(0xFFCF5146)
private val InfoAccent = Color(0xFFD4A04E)

const val MODES_HELP = "【Stickyモード】StickyStudyのやり方。ゴール（全部★）に向かってデックを前から順に進めます。" +
    "ミスした赤いStickyが先に出て、良くなるまで何度でも繰り返します。赤が多すぎる間は新しいStickyを入れません。" +
    "目標日を決めると、今日あと何問正解すればいいかが出ます。\n\n" +
    "【SRSモード】普通の間隔反復。正解するたびに色が進み、色ごとの待ち時間（標準 1・3・9・30日）が過ぎたら復習に戻ってきます。" +
    "1回の勉強で、期限が来たStickyと新しい赤を数枚だけ出します。終わりはなく、ずっと復習し続けます。\n\n" +
    "どちらも：わかる（→ 右スワイプ）で1色進む、余裕（↑ 上スワイプ）で一気に★、わからない（← 左スワイプ）で赤に戻ります（パス=-1なら1色だけ戻る）。"

@Composable
fun SettingsScreen(s: AppState) {
    val d = s.deck ?: return
    val st = s.settings
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) s.launch {
            s.flushSync()
            try {
                withContext(Dispatchers.IO) {
                    val text = s.store.exportAll()
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                }
                s.toast("書き出しました")
            } catch (e: Exception) {
                s.toast("書き出せませんでした")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) s.launch {
            try {
                val n = withContext(Dispatchers.IO) {
                    val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                    s.store.importAll(text)
                }
                s.reloadDeck()
                s.toast("${n}個のデックを読み込みました")
            } catch (e: Exception) {
                s.toast("読み込めませんでした（Sticky Cardsのバックアップではない？）")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = { FolderButton { s.library = true } },
            center = { TitleText("設定") },
            right = { BarButton("Help", { dialog = "help" }) },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("現在のデック（${d.name}）")
            NavRow("インポート", accent = DeckAccent) { dialog = "import" }
            NavRow("エクスポート", accent = DeckAccent) {
                val text = d.cards.joinToString("\n") { c ->
                    listOf(c.q, if (c.kind == CardKind.KANJI) c.readingLine else c.reading, c.meaning, LevelLabels[d.level(c)]).joinToString("\t")
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, d.name)
                ctx.startActivity(Intent.createChooser(send, d.name))
            }
            NavRow("リセット", accent = DeckAccent) { dialog = "reset" }
            NavRow("複製を削除", accent = DeckAccent) {
                val before = d.cards.size
                val seen = HashSet<String>()
                d.cards.retainAll { seen.add(it.key) }
                val n = before - d.cards.size
                if (n > 0) { d.cardsEdited = true; s.changed() }
                s.toast(if (n > 0) "${n}枚の複製を削除しました" else "複製はありません")
            }
            NavRow("色やスコアーを移動", accent = DeckAccent) { dialog = "transfer" }
            if (s.store.isAsset(d.id)) NavRow("初期状態に戻す", accent = DeckAccent) { dialog = "restore" }

            SectionHeader("勉強")
            NavRow("モード", if (d.mode == StudyMode.STICKY) "Sticky" else "SRS", StudyAccent) { dialog = "mode" }
            NavRow("スタイル", STYLES[d.style.coerceIn(0, STYLES.size - 1)], StudyAccent) { dialog = "style" }
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)
            NavRow("目標日", if (d.goalDate > 0) fmt.format(Date(d.goalDate)) else "なし", StudyAccent) { dialog = "goal" }
            SwitchRow("パス=-1", st.passMinusOne, StudyAccent, "わからない → 赤まで戻らず1色だけ戻る") { st.passMinusOne = it }
            SwitchRow("グレーSticky", st.greySticky, StudyAccent, "勉強中はStickyの色を隠す") { st.greySticky = it }
            SwitchRow("概要", st.summary, StudyAccent, "終わったら結果を表示") { st.summary = it }
            SwitchRow("書き方を直す", st.correctStrokes, StudyAccent, "間違った画を受け付けない（オフだと何も直さない）") { st.correctStrokes = it }
            SwitchRow("細かい「関連」を隠す", st.hideMinorRelated, StudyAccent, "よく使う言葉だけ表示") { st.hideMinorRelated = it }
            NavRow("SRS", null, StudyAccent) { s.srsSettings = true }

            SectionHeader("音声")
            val voice = s.app.voice
            val installed = remember(voice.installedRev, voice.packs) { voice.packs.count { voice.isInstalled(it.id) } }
            NavRow("音声パック（本物の声）", if (voice.packs.isEmpty()) null else "$installed/${voice.packs.size}", OtherAccent) { s.audioScreen = true }
            NavRow("自動音声", listOf("なし", "1回再生", "2回再生")[st.autoAudio.coerceIn(0, 2)], OtherAccent) { dialog = "audio" }

            SectionHeader("その他")
            SwitchRow("ミニアニメーション", st.miniAnim, OtherAccent, "詳細で書き順を動かす") { st.miniAnim = it }
            SwitchRow("一覧のアイコン", st.listBadge, OtherAccent, "一覧タブにStickyの数を表示") { st.listBadge = it }
            NavRow("現在の一覧の設定を標準にする", null, OtherAccent) {
                st.setBrowseDefault(d.browse)
                s.toast("新しいデックはこの一覧の設定になります")
            }
            SwitchRow("'Saved'に保存する", st.saveToSaved, OtherAccent, "オフ: 保存のたびにデックを選ぶ") { st.saveToSaved = it }
            NavRow("手書きの時の正確さ", listOf("低い", "普通", "高い")[st.writeAccuracy.coerceIn(0, 2)], OtherAccent) { dialog = "accuracy" }
            NavRow("バックアップを書き出す", null, OtherAccent) { exportLauncher.launch("sticky-cards-backup.json") }
            NavRow("バックアップを読み込む", null, OtherAccent) { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            NavRow("ダークモード", listOf("切", "入", "自動")[st.darkMode.coerceIn(0, 2)], OtherAccent) { dialog = "dark" }

            SectionHeader(" ")
            NavRow("GitHub: ${BuildConfig.GITHUB_REPO}", accent = InfoAccent) {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
                } catch (e: Exception) {
                    s.toast("開けませんでした")
                }
            }
            NavRow("データの出典", accent = InfoAccent) { dialog = "about" }
            Text(
                "Sticky Cards v${BuildConfig.VERSION_NAME}", color = LocalPal.current.sub, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(LocalPal.current.bg).padding(16.dp),
            )
            Spacer(Modifier.height(30.dp))
        }
    }

    val close = { dialog = "" }
    when (dialog) {
        "help" -> InfoDialog("使い方", MODES_HELP, close)
        "about" -> InfoDialog(
            "データの出典",
            "辞書: JMdict、漢字: KANJIDIC2（EDRDG、CC BY-SA 4.0）\n書き順: KanjiVG（Ulrich Apel、CC BY-SA 3.0）\n" +
                "例文: Tanaka Corpus / Tatoeba（CC BY 2.0 FR）\nJLPTのレベル: kanji-data（David Gouveia）\n" +
                "JLPT単語: open-anki-jlpt-decks（Jonathan Wallerのリスト、CC BY）\nニュース: BBC News Japan / NHKのRSS\n" +
                "録音: Kanji alive（CC BY 4.0）、WaniKani / Tofugu（CC BY-SA 4.0）\n" +
                "音声合成: ${s.app.voice.voiceCredit ?: "VOICEVOX:九州そら"}\n\n" +
                "StickyStudy（Justin Nightingale）にインスパイアされた個人用アプリです。",
            close,
        )
        "mode" -> ChoiceDialog("モード", listOf("Stickyモード（ゴールまで）", "SRSモード（間隔反復）"), d.mode.ordinal, MODES_HELP, close) {
            d.mode = StudyMode.entries[it]; s.changed()
        }
        "style" -> ChoiceDialog("スタイル", STYLES.mapIndexed { i, t -> "$t　${STYLE_HELP[i]}" }, d.style, null, close) {
            d.style = it; s.changed()
        }
        "audio" -> ChoiceDialog("自動音声", listOf("なし", "1回再生", "2回再生"), st.autoAudio, "言葉とかなは答えを見た時に読み上げます（音声パックの本物の声、なければ端末の音声合成）。", close) { st.autoAudio = it }
        "accuracy" -> ChoiceDialog("手書きの時の正確さ", listOf("低い", "普通", "高い"), st.writeAccuracy, null, close) { st.writeAccuracy = it }
        "dark" -> ChoiceDialog("ダークモード", listOf("切", "入", "自動（スマホに合わせる）"), st.darkMode, null, close) { st.darkMode = it }
        "goal" -> GoalDialog(s, d, close)
        "reset" -> ChoiceDialog("リセット（${d.name}）", listOf("色をリセット（全部赤に）", "成績をリセット（正解・不正解の数）", "両方"), -1, null, close) { i ->
            for (c in d.cards) {
                val stt = d.peek(c) ?: continue
                if (i == 0 || i == 2) stt.resetColour()
                if (i == 1 || i == 2) stt.resetStats()
            }
            if (i == 1 || i == 2) { d.history.clear(); d.totalMs = 0; d.lastStudied = 0 }
            s.changed()
            s.toast("リセットしました")
        }
        "restore" -> ConfirmDialog("初期状態に戻す", "「${d.name}」の変更と成績をすべて消して、最初の状態に戻します。", close) {
            s.launch {
                withContext(Dispatchers.IO) { s.store.restore(d.id) }
                s.reloadDeck()
                s.toast("初期状態に戻しました")
            }
        }
        "transfer" -> DeckPicker(s, "どのデックから色とスコアーを移す？", onPick = { id ->
            dialog = ""
            transferProgress(s, d, id)
        }, onDismiss = close)
        "import" -> ImportDialog(s, d, close)
    }
}

private fun transferProgress(s: AppState, d: Deck, fromId: String) {
    s.launch {
        val other = withContext(Dispatchers.IO) { s.store.load(fromId) }
        var n = 0
        for (c in d.cards) {
            val st = other.peek(c) ?: continue
            if (st.isDefault()) continue
            d.state(c).copyFrom(st)
            n++
        }
        s.changed()
        s.toast("${n}枚の色とスコアーを移しました")
    }
}

@Composable
private fun ImportDialog(s: AppState, d: Deck, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("インポート（${d.name}）") },
        text = {
            Column {
                Text("1行に1枚。「問題 [タブ] 読み [タブ] 意味」か、漢字・言葉だけ（読みと意味は辞書から自動）。", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp), label = { Text("貼り付け") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cards = ArrayList<Card>()
                for (raw in text.lines()) {
                    val line = raw.trim()
                    if (line.isEmpty()) continue
                    val p = line.split('\t')
                    cards += makeCard(s, p[0].trim(), p.getOrElse(1) { "" }.trim(), p.getOrElse(2) { "" }.trim())
                }
                var n = 0
                val have = d.cards.mapTo(HashSet()) { it.key }
                for (c in cards) if (have.add(c.key)) { d.cards += c; n++ }
                if (n > 0) { d.cardsEdited = true; s.changed() }
                s.toast("${n}枚を追加しました")
                onDone()
            }) { Text("追加") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("キャンセル") } },
    )
}

@Composable
fun ChoiceDialog(title: String, options: List<String>, selected: Int, help: String?, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (help != null) {
                    Text(help, fontSize = 13.sp, color = Grey)
                    Spacer(Modifier.height(10.dp))
                }
                options.forEachIndexed { i, o ->
                    Text(
                        (if (i == selected) "✓ " else "　") + o, fontSize = 17.sp,
                        fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == selected) Accent else LocalPal.current.text,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(i); onDismiss() }.padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, fontSize = 15.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onOk(); onDismiss() }) { Text("OK", color = Color(0xFFE53935)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

@Composable
fun SrsSettingsScreen(s: AppState) {
    BackHandler { s.srsSettings = false }
    val st = s.settings
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize()) {
        TopBar(left = { BackButton("設定", { s.srsSettings = false }) }, center = { TitleText("SRS") })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(MODES_HELP, color = pal.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().background(pal.row).padding(16.dp))
            SectionHeader("待ち時間（SRSモード：この色になってから次の復習まで）")
            SliderRow("2 オレンジ", st.int1, 1..14, { "${it}日" }, levelColor(1)) { st.int1 = it }
            SliderRow("3 黄色", st.int2, 1..30, { "${it}日" }, levelColor(2)) { st.int2 = it }
            SliderRow("4 黄緑", st.int3, 1..60, { "${it}日" }, levelColor(3)) { st.int3 = it }
            SliderRow("★ 緑", st.int4, 1..180, { "${it}日" }, levelColor(4)) { st.int4 = it }
            Text(
                "赤から★の次の復習まで: 合計 ${st.int1 + st.int2 + st.int3 + st.int4}日",
                color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp),
            )
            SectionHeader("赤（新しいSticky）")
            SliderRow("1回に入れる新しい赤", st.newPerSession, 1..50, { "${it}枚" }, levelColor(0)) { st.newPerSession = it }
            SwitchRow("不正解の多いものを先に", st.mostIncorrectFirst) { st.mostIncorrectFirst = it }
            SectionHeader("Stickyモード")
            SliderRow("★をもう一度出す", st.recycleGreenDays, 0..90, { if (it == 0) "しない" else "${it}日後" }) { st.recycleGreenDays = it }
            Spacer(Modifier.height(16.dp))
            NavRow("標準に戻す", titleColor = Color(0xFFE53935)) {
                st.int1 = 1; st.int2 = 3; st.int3 = 9; st.int4 = 30
                st.newPerSession = 10; st.recycleGreenDays = 0; st.mostIncorrectFirst = true
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
