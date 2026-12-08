package com.lamboorg.stickycards.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lamboorg.stickycards.StickyApp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.DeckStore
import com.lamboorg.stickycards.data.DictDb
import com.lamboorg.stickycards.data.Entry
import com.lamboorg.stickycards.data.NewsItem
import com.lamboorg.stickycards.data.PackInfo
import com.lamboorg.stickycards.data.VoiceClip
import com.lamboorg.stickycards.data.Session
import com.lamboorg.stickycards.study.StudySession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

sealed class Detail {
    /** Stickies from the current deck; swipe between them. */
    class Cards(val cards: List<Card>, val start: Int) : Detail()
    class KanjiChar(val c: String) : Detail()
    class Word(val entry: Entry) : Detail()
}

class AppState(val app: StickyApp, private val scope: CoroutineScope) {
    val settings get() = app.settings
    val store get() = app.store
    val dict: DictDb? get() = app.dict

    var ready by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var error by mutableStateOf<String?>(null)

    var tab by mutableIntStateOf(app.settings.tab)
    var deck by mutableStateOf<Deck?>(null)
        private set

    /** Bumped on every change to the open deck so screens recompute. */
    var rev by mutableIntStateOf(0)
        private set

    var library by mutableStateOf(false)
    var listSettings by mutableStateOf(false)
    var srsSettings by mutableStateOf(false)
    var goalOpen by mutableStateOf(false)
    var session by mutableStateOf<StudySession?>(null)
    var article by mutableStateOf<NewsItem?>(null)
    val details = mutableStateListOf<Detail>()
    var message by mutableStateOf<String?>(null)

    var dictMode by mutableIntStateOf(0)
    var dictQuery by mutableStateOf("")
    var translateText by mutableStateOf("")
    var addDialog by mutableStateOf(false)
    var audioScreen by mutableStateOf(false)
    var packPrompt by mutableStateOf<PackInfo?>(null)
    val downloads = mutableStateMapOf<String, Float>()
    private val prompted = HashSet<String>()

    private var saveJob: Job? = null

    /** A dark screen is on top, so the status bar icons must be light. */
    val darkTop: Boolean get() = session != null || details.isNotEmpty() || article != null
    val darkBottom: Boolean get() = session != null || article != null

    fun start() {
        app.flush = { flushSync() }
        scope.launch {
            try {
                withContext(Dispatchers.IO) { app.openDict { p -> progress = p } }
                val d = withContext(Dispatchers.IO) { app.store.load(app.settings.currentDeck) }
                deck = d
                rev++
                ready = true
                // the voice pack list + word index are small; fetch them quietly so 音声 knows what exists
                if (!app.voice.hasIndex) try {
                    app.voice.refresh()
                } catch (e: Exception) {
                    // offline: try again from the 音声パック screen
                }
            } catch (e: Exception) {
                error = e.toString()
            }
        }
    }

    fun selectTab(t: Int) {
        tab = t
        settings.tab = t
    }

    fun openDeck(id: String) {
        flushSync()
        goalOpen = false
        scope.launch {
            val d = withContext(Dispatchers.IO) { store.load(id) }
            if (store.builtin(id) == null && d.browse == com.lamboorg.stickycards.data.BrowseOpts() && d.cards.isEmpty()) {
                d.browse = settings.browseDefault()
            }
            deck = d
            settings.currentDeck = id
            rev++
        }
    }

    /** Call after mutating the open deck. */
    fun changed() {
        rev++
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(700)
            saveAsync()
        }
    }

    private suspend fun saveAsync() {
        val d = deck ?: return
        val json = store.toJson(d)
        val counts = d.counts()
        val name = d.name
        val size = d.cards.size
        val last = d.lastStudied
        val user = store.builtin(d.id) == null
        withContext(Dispatchers.IO) { store.write(d.id, json, name, size, counts, last, user) }
    }

    fun flushSync() {
        saveJob?.cancel()
        saveJob = null
        val d = deck ?: return
        try {
            store.save(d)
        } catch (e: Exception) {
            // nothing sensible to do on the way to the background
        }
    }

    fun toast(s: String) {
        message = s
        scope.launch {
            delay(2200)
            if (message == s) message = null
        }
    }

    // ------------------------------------------------------------------ audio

    /** 音声 for a sticky: a real recording or VOICEVOX clip when there is one, else the phone's TTS reading the kana. */
    fun speakCard(c: Card, times: Int = 1) {
        when (c.kind) {
            CardKind.KANJI -> {
                if (playClip(app.voice.kanjiClip(c.q), times)) return
                val parts = c.on.split('、') + c.kun.split('、').map { it.replace(".", "").replace("-", "") }
                tts(parts.filter { it.isNotBlank() }.distinct().take(6).joinToString("、"), times)
            }
            CardKind.KANA -> tts(c.q, times)
            CardKind.WORD -> speakWord(c.q, c.reading, times)
        }
    }

    fun speakWord(word: String, reading: String, times: Int = 1) {
        val e = dict?.findEntry(word, reading.ifEmpty { null })
        val forms = if (e != null) e.kanji + e.kana else emptyList()
        val clips = app.voice.clipsFor(word, reading.ifEmpty { e?.reading ?: "" }, forms, settings.kansaiVoice)
        for (c in clips) {
            val f = app.voice.fileOf(c)
            if (f != null) {
                app.voice.play(f, times)
                return
            }
        }
        clips.firstOrNull()?.let { offerPack(it) }
        // TTS gets the kana, never the kanji, so it can't pick a wrong reading
        tts(reading.ifEmpty { e?.reading ?: word }, times)
    }

    private fun playClip(clip: VoiceClip?, times: Int): Boolean {
        if (clip == null) return false
        val f = app.voice.fileOf(clip)
        if (f != null) {
            app.voice.play(f, times)
            return true
        }
        offerPack(clip)
        return false
    }

    private fun offerPack(c: VoiceClip) {
        val p = app.voice.packOf(c) ?: return
        if (!downloads.containsKey(p.id) && prompted.add(p.id)) packPrompt = p
    }

    private fun tts(kana: String, times: Int) {
        if (settings.ttsFallback && app.speaker.speak(kana, times)) return
        if (packPrompt != null) return
        toast(if (app.voice.hasIndex) "この言葉の録音はまだありません" else "設定 → 音声パックで本物の音声をダウンロードできます")
    }

    fun downloadPack(p: PackInfo) {
        if (downloads.containsKey(p.id)) return
        downloads[p.id] = 0f
        scope.launch {
            try {
                var last = 0f
                app.voice.download(p) { f ->
                    if (f - last >= 0.01f || f >= 1f) {
                        last = f
                        scope.launch { if (downloads.containsKey(p.id)) downloads[p.id] = f }
                    }
                }
                toast("「${p.name}」をダウンロードしました")
            } catch (e: Exception) {
                toast("ダウンロードできませんでした（${p.name}）")
            } finally {
                downloads.remove(p.id)
            }
        }
    }

    fun reloadDeck() {
        val id = deck?.id ?: settings.currentDeck
        deck = null
        openDeck(id)
    }

    // ------------------------------------------------------------------ study

    fun startSession() {
        val d = deck ?: return
        val s = StudySession(d, d.mode, settings.srs(), Random(System.nanoTime()), System.currentTimeMillis())
        session = s
    }

    fun endSession() {
        val s = session ?: return
        val d = deck
        session = null
        if (d != null && s.answered > 0) {
            val now = System.currentTimeMillis()
            val ms = now - s.startedAt
            d.history += Session(s.startedAt, ms, d.counts(), s.answered, s.correct)
            d.totalMs += ms
            d.lastStudied = now
            changed()
        }
    }

    // ------------------------------------------------------------------ cards

    fun addCardToCurrent(card: Card): Boolean {
        val d = deck ?: return false
        if (d.cards.any { it.key == card.key }) return false
        d.cards += card
        d.cardsEdited = true
        changed()
        return true
    }

    /** 保存: to the Saved deck, or to a deck picked by the user. */
    fun saveCardTo(id: String, card: Card) {
        val d = deck
        if (d != null && d.id == id) {
            toast(if (addCardToCurrent(card)) "「${d.name}」に保存しました" else "もう入っています")
            return
        }
        scope.launch {
            val added = withContext(Dispatchers.IO) { store.addTo(id, card) }
            val name = store.builtin(id)?.name ?: "デック"
            toast(if (added) "「$name」に保存しました" else "もう入っています")
        }
    }

    fun addHistory(e: Entry) {
        val card = Card(CardKind.WORD, e.word, e.reading, e.shortGloss())
        val d = deck
        if (d != null && d.id == DeckStore.HISTORY) {
            d.cards.removeAll { it.key == card.key }
            d.cards.add(0, card)
            d.cardsEdited = true
            changed()
            return
        }
        scope.launch(Dispatchers.IO) { store.addTo(DeckStore.HISTORY, card, max = 300, front = true) }
    }

    fun showFiltered(level: Int) {
        val d = deck ?: return
        d.browse = d.browse.copy(filter = level)
        changed()
        selectTab(0)
    }

    fun share(text: String) {
        translateText = text.take(4000)
        dictMode = 1
        selectTab(3)
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)
}
