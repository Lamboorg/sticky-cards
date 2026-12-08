package com.lamboorg.stickycards.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import com.lamboorg.stickycards.data.DeckInfo
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
    "勉強タブのカレンダーでゴールの日を決めると、毎日あと何問正解すればいいかが出ます。\n\n" +
    "【SRSモード】普通の間隔反復。正解するたびに色が進み、色ごとの待ち時間（標準 1・3・9・30日）が過ぎたら復習に戻ってきます。" +
    "1回の勉強で、期限が来たStickyと新しい赤を数枚だけ出します。終わりはなく、ずっと復習し続けます。\n\n" +
    "どちらも：✓ わかる（右スワイプ）で1色進む、★ 余裕で一気に★、✗ わからない（左スワイプ）で赤に戻ります（パス=-1なら1色だけ戻る）。" +
    "漢字とかなは手で書いて、最後の画のあと見本と並べて比べます。言葉は見て思い出せたかどうかです。"

@Composable
fun SettingsScreen(s: AppState) {
    val d = s.deck ?: return
    @Suppress("UNUSED_VARIABLE") val rev = s.rev  // deck fields aren't state; this redraws after s.changed()
    val st = s.settings
    val ctx = LocalContext.current
    var page by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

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

    val back = { page = "" }
    when (page) {
        "help" -> return TextPage("使い方", "設定", MODES_HELP, back)
        "about" -> return TextPage(
            "データの出典", "設定",
            "辞書: JMdict、漢字: KANJIDIC2（EDRDG、CC BY-SA 4.0）\n書き順: KanjiVG（Ulrich Apel、CC BY-SA 3.0）\n" +
                "例文: Tanaka Corpus / Tatoeba（CC BY 2.0 FR）\nJLPTのレベル: kanji-data（David Gouveia）\n" +
                "JLPT単語: open-anki-jlpt-decks（Jonathan Wallerのリスト、CC BY）\nニュース: BBC News Japan / NHKのRSS\n" +
                "録音: Kanji alive（CC BY 4.0）、WaniKani / Tofugu（CC BY-SA 4.0）\n" +
                "音声合成: ${s.app.voice.voiceCredit ?: "VOICEVOX:九州そら"}\n\n" +
                "StickyStudy（Justin Nightingale）にインスパイアされた個人用アプリです。",
            back,
        )
        "mode" -> return ChoicePage(
            "モード", "設定", listOf("Stickyモード（ゴールまで）", "SRSモード（間隔反復）"), d.mode.ordinal, MODES_HELP, StudyAccent, back,
        ) { d.mode = StudyMode.entries[it]; s.changed() }
        "style" -> return ChoicePage(
            "スタイル", "設定",
            listOf("$STYLE_AUTO　$STYLE_AUTO_HELP") + STYLES.mapIndexed { i, t -> "$t　${STYLE_HELP[i]}" },
            d.style + 1, "自動のままなら、漢字とかなは手で書いて見本と比べ、言葉は見て思い出します。", StudyAccent, back,
        ) { d.style = it - 1; s.changed() }
        "audio" -> return ChoicePage(
            "自動音声", "設定", listOf("なし", "1回再生", "2回再生"), st.autoAudio,
            "言葉とかなは答えを見た時に読み上げます（音声パックの本物の声、なければ端末の音声合成）。", OtherAccent, back,
        ) { st.autoAudio = it }
        "accuracy" -> return ChoicePage("手書きの時の正確さ", "設定", listOf("低い", "普通", "高い"), st.writeAccuracy, "「書き方を直す」がオンの時だけ使います。", OtherAccent, back) { st.writeAccuracy = it }
        "dark" -> return ChoicePage("ダークモード", "設定", listOf("切", "入", "自動（スマホに合わせる）"), st.darkMode, null, OtherAccent, back) { st.darkMode = it }
        "goal" -> return GoalScreen(s, d, "設定", back)
        "reset" -> return ResetPage(s, d, back)
        "restore" -> return ActionPage(
            "初期状態に戻す", "設定", "「${d.name}」の変更と成績をすべて消して、最初の状態に戻します。", "初期状態に戻す", back,
        ) {
            s.launch {
                withContext(Dispatchers.IO) { s.store.restore(d.id) }
                s.reloadDeck()
                s.toast("初期状態に戻しました")
            }
            back()
        }
        "transfer" -> return DeckListPage(s, "色やスコアーを移動", "設定", "どのデックから色とスコアーを移す？", exclude = d.id, onBack = back) { id ->
            transferProgress(s, d, id)
            back()
        }
        "import" -> return ImportPage(s, d, back)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = { FolderButton { s.library = true } },
            center = { TitleText("設定") },
            right = { BarButton("Help", { page = "help" }) },
        )
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            SectionHeader("現在のデック（${d.name}）")
            NavRow("インポート", accent = DeckAccent) { page = "import" }
            NavRow("エクスポート", accent = DeckAccent) {
                val text = d.cards.joinToString("\n") { c ->
                    listOf(c.q, if (c.kind == CardKind.KANJI) c.readingLine else c.reading, c.meaning, LevelLabels[d.level(c)]).joinToString("\t")
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, d.name)
                ctx.startActivity(Intent.createChooser(send, d.name))
            }
            NavRow("リセット", accent = DeckAccent) { page = "reset" }
            NavRow("複製を削除", accent = DeckAccent) {
                val before = d.cards.size
                val seen = HashSet<String>()
                d.cards.retainAll { seen.add(it.key) }
                val n = before - d.cards.size
                if (n > 0) { d.cardsEdited = true; s.changed() }
                s.toast(if (n > 0) "${n}枚の複製を削除しました" else "複製はありません")
            }
            NavRow("色やスコアーを移動", accent = DeckAccent) { page = "transfer" }
            if (s.store.isAsset(d.id)) NavRow("初期状態に戻す", accent = DeckAccent) { page = "restore" }

            SectionHeader("勉強")
            NavRow("モード", if (d.mode == StudyMode.STICKY) "Sticky" else "SRS", StudyAccent) { page = "mode" }
            NavRow("スタイル", styleLabel(d.style), StudyAccent) { page = "style" }
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)
            if (d.mode == StudyMode.STICKY) {
                NavRow("ゴール", if (d.goalDate > 0) fmt.format(Date(d.goalDate)) else "なし", StudyAccent) { page = "goal" }
            } else {
                NavRow("ゴール", "Stickyモードのみ", StudyAccent) { s.toast("ゴールはStickyモードで使えます") }
            }
            SwitchRow("パス=-1", st.passMinusOne, StudyAccent, "わからない → 赤まで戻らず1色だけ戻る") { st.passMinusOne = it }
            SwitchRow("グレーSticky", st.greySticky, StudyAccent, "勉強中はStickyの色を隠す") { st.greySticky = it }
            SwitchRow("概要", st.summary, StudyAccent, "終わったら結果を表示") { st.summary = it }
            SwitchRow("書き方を直す", st.correctStrokes, StudyAccent, "間違った画を受け付けない（オフ: 自由に書いて見本と比べる）") { st.correctStrokes = it }
            SwitchRow("細かい「関連」を隠す", st.hideMinorRelated, StudyAccent, "よく使う言葉だけ表示") { st.hideMinorRelated = it }
            NavRow("SRS", null, StudyAccent) { s.srsSettings = true }

            SectionHeader("音声")
            val voice = s.app.voice
            val installed = remember(voice.installedRev, voice.packs) { voice.packs.count { voice.isInstalled(it.id) } }
            NavRow("音声パック（本物の声）", if (voice.packs.isEmpty()) null else "$installed/${voice.packs.size}", OtherAccent) { s.audioScreen = true }
            NavRow("自動音声", listOf("なし", "1回再生", "2回再生")[st.autoAudio.coerceIn(0, 2)], OtherAccent) { page = "audio" }

            SectionHeader("その他")
            SwitchRow("ミニアニメーション", st.miniAnim, OtherAccent, "詳細で書き順を動かす") { st.miniAnim = it }
            SwitchRow("一覧のアイコン", st.listBadge, OtherAccent, "一覧タブにStickyの数を表示") { st.listBadge = it }
            NavRow("現在の一覧の設定を標準にする", null, OtherAccent) {
                st.setBrowseDefault(d.browse)
                s.toast("新しいデックはこの一覧の設定になります")
            }
            SwitchRow("'Saved'に保存する", st.saveToSaved, OtherAccent, "オフ: 保存のたびにデックを選ぶ") { st.saveToSaved = it }
            NavRow("手書きの時の正確さ", listOf("低い", "普通", "高い")[st.writeAccuracy.coerceIn(0, 2)], OtherAccent) { page = "accuracy" }
            NavRow("バックアップを書き出す", null, OtherAccent) { exportLauncher.launch("sticky-cards-backup.json") }
            NavRow("バックアップを読み込む", null, OtherAccent) { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            NavRow("ダークモード", listOf("切", "入", "自動")[st.darkMode.coerceIn(0, 2)], OtherAccent) { page = "dark" }

            SectionHeader(" ")
            NavRow("GitHub: ${BuildConfig.GITHUB_REPO}", accent = InfoAccent) {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
                } catch (e: Exception) {
                    s.toast("開けませんでした")
                }
            }
            NavRow("データの出典", accent = InfoAccent) { page = "about" }
            Text(
                "Sticky Cards v${BuildConfig.VERSION_NAME}", color = LocalPal.current.sub, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(LocalPal.current.bg).padding(16.dp),
            )
            Spacer(Modifier.height(30.dp))
        }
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

/** リセット: pick what to reset, then the red button. */
@Composable
private fun ResetPage(s: AppState, d: Deck, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    var what by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton("設定", onBack) }, center = { TitleText("リセット") })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(d.name)
            listOf("色をリセット（全部赤に）", "成績をリセット（正解・不正解の数と履歴）", "両方").forEachIndexed { i, label ->
                RowCell(DeckAccent, onClick = { what = i }) {
                    Text(label, fontSize = 17.sp, color = pal.text, modifier = Modifier.weight(1f))
                    if (i == what) GlyphIcon(Glyph.CHECK, Accent, Modifier.size(18.dp))
                }
            }
            SectionHeader(" ")
            RowCell(onClick = {
                for (c in d.cards) {
                    val stt = d.peek(c) ?: continue
                    if (what == 0 || what == 2) stt.resetColour()
                    if (what == 1 || what == 2) stt.resetStats()
                }
                if (what == 1 || what == 2) { d.history.clear(); d.totalMs = 0; d.lastStudied = 0 }
                s.changed()
                s.toast("リセットしました")
                onBack()
            }) {
                Text("リセットする", fontSize = 17.sp, color = Color(0xFFE53935), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
            Text("元に戻せません。", color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(18.dp))
        }
    }
}

/** A page with an explanation and one red button (instead of a confirm pop-up). */
@Composable
private fun ActionPage(title: String, back: String, text: String, action: String, onBack: () -> Unit, onAction: () -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton(back, onBack) }, center = { TitleText(title) })
        Text(text, color = pal.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(top = 18.dp).background(pal.row).padding(18.dp))
        Spacer(Modifier.height(18.dp))
        RowCell(onClick = onAction) {
            Text(action, fontSize = 17.sp, color = Color(0xFFE53935), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

/** Pick a deck from a list page. */
@Composable
fun DeckListPage(s: AppState, title: String, back: String, header: String, exclude: String?, onBack: () -> Unit, onPick: (String) -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    val decks by produceState<List<DeckInfo>>(emptyList()) { value = withContext(Dispatchers.IO) { s.store.list() }.filter { it.id != exclude } }
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton(back, onBack) }, center = { TitleText(title) })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(header)
            for (info in decks) NavRow(info.name, "${info.count}", DeckAccent) { onPick(info.id) }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun ImportPage(s: AppState, d: Deck, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    var text by remember { mutableStateOf("") }
    fun add() {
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
        onBack()
    }
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton("設定", onBack) }, center = { TitleText("インポート") }, right = { BarButton("追加", { add() }) })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(
                "「${d.name}」に追加。1行に1枚。「問題 [タブ] 読み [タブ] 意味」か、漢字・言葉だけ（読みと意味は辞書から自動）。",
                color = pal.sub, fontSize = 14.sp,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp), label = { Text("貼り付け") })
        }
    }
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
